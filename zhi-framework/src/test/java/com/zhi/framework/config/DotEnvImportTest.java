package com.zhi.framework.config;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 实测 {@code spring.config.import: optional:file:./.env[.properties]} 的实际行为（Spring Boot 3.5.16）。
 *
 * <p>实测结论：</p>
 * <ul>
 *   <li>{@code [.properties]} 后缀提示有效：无扩展名的 .env 会按 properties 解析；</li>
 *   <li>{@code optional:} 有效：文件不存在时启动继续，占位符走默认值；</li>
 *   <li><b>{@code ./} 相对进程工作目录，不是相对配置文件所在目录</b>，
 *       也是 {@code application.yml} 里同时写 {@code ./} 与 {@code ../} 两个 location 的原因。</li>
 * </ul>
 *
 * <p>为什么用子进程：切换 cwd 只能靠子进程，改 {@code user.dir} 属性对文件解析无效。
 * 子进程用的是测试类自身的 classpath，不加载任何 autoconfiguration，也不会碰数据库/Redis。</p>
 */
class DotEnvImportTest
{
    private static final String IMPORT = "spring.config.import=optional:file:./.env[.properties]";

    @Test
    @DisplayName("工作目录里有 .env：能被读到，并被占位符解析")
    void dotEnvInWorkingDirectoryIsLoaded(@TempDir Path dir) throws Exception
    {
        write(dir, ".env", String.join("\n",
                "DB_HOST=db-from-dotenv",
                "DB_PASSWORD=p@ss=word",
                "SECURITY_VALIDATION_ENABLED=false"));
        write(dir, "application.properties", String.join("\n",
                IMPORT,
                "probe.db-host=${DB_HOST:unset}",
                "probe.db-password=${DB_PASSWORD:unset}",
                "probe.security-validation=${SECURITY_VALIDATION_ENABLED:unset}"));

        String out = runBoot(dir);

        assertTrue(out.contains("probe.db-host=db-from-dotenv"),
                ".env 里的值必须能被 yml 的占位符解析出来，实际输出：" + out);
        assertTrue(out.contains("probe.db-password=p@ss=word"),
                "值里含 = 时必须整体保留，不能被截断：" + out);
        assertTrue(out.contains("probe.security-validation=false"),
                "开关类变量同样生效（宽松绑定到 security.validation.enabled）：" + out);
    }

    @Test
    @DisplayName("./.env 只相对工作目录；别处的 .env 不会被误读")
    void dotEnvOutsideWorkingDirectoryIsSkipped(@TempDir Path dir, @TempDir Path elsewhere) throws Exception
    {
        write(elsewhere, ".env", "DB_HOST=should-not-be-read");
        write(dir, "application.properties", String.join("\n", IMPORT, "probe.db-host=${DB_HOST:unset}"));

        String out = runBoot(dir);

        assertTrue(out.contains("probe.db-host=unset"),
                "工作目录之外的 .env 不应被读到，实际输出：" + out);
    }

    @Test
    @DisplayName("父目录 .env 需要显式 ../.env 才能读到（application.yml 的双兜底）")
    void parentDotEnvNeedsExplicitLocation(@TempDir Path parent) throws Exception
    {
        Path child = Files.createDirectories(parent.resolve("zhi-admin"));
        write(parent, ".env", "DB_HOST=parent-dotenv");
        write(child, "application.properties", String.join("\n",
                "spring.config.import=optional:file:./.env[.properties],optional:file:../.env[.properties]",
                "probe.db-host=${DB_HOST:unset}"));

        String out = runBoot(child);

        assertTrue(out.contains("probe.db-host=parent-dotenv"),
                "../.env 兜底必须生效，否则从 zhi-admin/ 启动读不到仓库根的 .env：" + out);
    }

    @Test
    @DisplayName(".env 里空值就是空串，其余变量不受影响")
    void dotEnvEmptyValueStaysEmpty(@TempDir Path dir) throws Exception
    {
        write(dir, ".env", String.join("\n",
                "QUOTED=abc123",
                "EMPTY_VAL=",
                "OTHER=kept"));
        write(dir, "application.properties", String.join("\n",
                IMPORT,
                "probe.quoted=${QUOTED:unset}",
                "probe.empty=${EMPTY_VAL:unset}",
                "probe.other=${OTHER:unset}"));

        String out = runBoot(dir);

        assertTrue(out.contains("probe.quoted=abc123"), out);
        assertTrue(out.contains("probe.empty=<>"), "空值行解析成空串，不回落到默认值：" + out);
        assertTrue(out.contains("probe.other=kept"), out);
    }

    private void write(Path dir, String name, String content) throws Exception
    {
        Files.writeString(dir.resolve(name), content, StandardCharsets.UTF_8);
    }

    /**
     * 在 {@code dir} 作为工作目录的子进程里跑一次真实 Boot 启动，返回它打印的 probe 行。
     */
    private String runBoot(Path dir) throws Exception
    {
        String javaHome = System.getProperty("java.home");
        String javaBin = Path.of(javaHome, "bin", "java").toString();

        ProcessBuilder builder = new ProcessBuilder(List.of(
                javaBin,
                "-Dspring.devtools.restart.enabled=false",
                "-cp", System.getProperty("java.class.path"),
                ProbeMain.class.getName()));
        builder.directory(dir.toFile());
        builder.redirectErrorStream(true);

        Process process = builder.start();
        String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        if (!process.waitFor(60, TimeUnit.SECONDS))
        {
            process.destroyForcibly();
            throw new IllegalStateException("子进程超时");
        }
        return output;
    }
}
