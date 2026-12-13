package com.zhi.web.config;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 博客设置缓存驱逐守卫（源码级契约，跨产物）。
 *
 * <p>前台 {@code GET /common/blog/setting} 把设置缓存到 Redis {@code blog:settings:all}（600s）。
 * 任何写 {@code blog_setting} 的入口如果漏了 {@code @BlogCacheEvict(CacheConstants.BLOG_SETTINGS_ALL)}，
 * 后台改完开关前台最长 10 分钟才生效——这类 bug 无法被单元测试发现，只能扫源码。
 *
 * <p>历史回归：{@code SysProfileController#avatar} 曾经直接写 {@code blog_avatar} 却不驱逐缓存。
 */
class SettingCacheEvictPolicyTest
{
    /** 写 blog_setting 的服务方法名片段。 */
    private static final List<String> SETTING_WRITERS = List.of(
            "insertBlogSetting", "updateBlogSetting", "deleteBlogSetting",
            "updateSettingValueByKey", "updateByKey");

    @Test
    @DisplayName("写 blog_setting 的 controller 方法必须带 @BlogCacheEvict(BLOG_SETTINGS_ALL)")
    void settingWritersMustEvictCache() throws IOException
    {
        Path root = repoRoot();
        List<String> offenders = new ArrayList<>();

        List<Path> scans = List.of(root.resolve("zhi-admin"), root.resolve("zhi-system"),
                root.resolve("zhi-framework"), root.resolve("zhi-common"));

        for (Path scanRoot : scans)
        {
            try (Stream<Path> files = Files.walk(scanRoot))
            {
                files.filter(Files::isRegularFile)
                        .filter(p -> p.toString().endsWith("Controller.java"))
                        .filter(p -> !p.toString().contains("/src/test/"))
                        .forEach(p -> collectOffenders(root, p, offenders));
            }
        }

        assertTrue(offenders.isEmpty(),
                "以下 controller 方法写了 blog_setting 却没有 @BlogCacheEvict(BLOG_SETTINGS_ALL)：\n"
                        + String.join("\n", offenders));
    }

    @Test
    @DisplayName("CacheAspect 的驱逐切点仍按 @annotation 生效（语义未被改坏）")
    void evictAspectStillBindsToAnnotation() throws IOException
    {
        String aspect = Files.readString(repoRoot().resolve(
                "zhi-common/src/main/java/com/zhi/common/cache/aspect/CacheAspect.java"));
        assertTrue(aspect.contains("@Around(\"@annotation(blogCacheEvict)\")"),
                "CacheAspect 的 @Around 切点不再是 @annotation(blogCacheEvict)，注解将失效");
        assertTrue(aspect.contains("clearAllBlogCache") || aspect.contains("delete("),
                "CacheAspect 未真正删除缓存");
    }

    private void collectOffenders(Path root, Path file, List<String> offenders)
    {
        String source;
        try
        {
            source = Files.readString(file);
        }
        catch (IOException e)
        {
            return;
        }
        String[] lines = source.split("\n");
        for (int i = 0; i < lines.length; i++)
        {
            if (!isSettingWrite(lines[i]))
            {
                continue;
            }
            // 向上找同一个方法上方的注解块（遇到上一个方法签名或类声明就停）
            // 先判断所在方法是不是对外入口：private 辅助方法不挂注解，
            // 由调用它的 public 方法负责驱逐，跳过即可
            boolean inPrivateHelper = false;
            boolean annotated = false;
            for (int j = i - 1; j >= 0 && j >= i - 40; j--)
            {
                String up = lines[j].trim();
                if (up.startsWith("private ") && up.contains("(") && up.endsWith("{"))
                {
                    inPrivateHelper = true;
                    break;
                }
                if (up.startsWith("public class") || up.startsWith("protected ") && up.contains("(") && up.endsWith("{"))
                {
                    break;
                }
                if (up.contains("@BlogCacheEvict") && up.contains("BLOG_SETTINGS_ALL"))
                {
                    annotated = true;
                    break;
                }
            }
            if (inPrivateHelper)
            {
                continue;
            }
            if (!annotated)
            {
                offenders.add(root.relativize(file) + ":" + (i + 1) + "  " + lines[i].trim());
            }
        }
    }

    private boolean isSettingWrite(String line)
    {
        String trimmed = line.trim();
        if (trimmed.startsWith("*") || trimmed.startsWith("//"))
        {
            return false;
        }
        // 排除 mapper / service 层的同名调用：只认 controller 里对 blog_setting 的写
        return SETTING_WRITERS.stream().anyMatch(w -> trimmed.contains("." + w + "("))
                && !trimmed.contains("blogSettingMapper");
    }

    private Path repoRoot()
    {
        Path p = Path.of("").toAbsolutePath();
        while (p != null && !(Files.exists(p.resolve("zhi-admin")) && Files.exists(p.resolve("pom.xml"))))
        {
            p = p.getParent();
        }
        if (p == null)
        {
            throw new IllegalStateException("找不到仓库根");
        }
        return p;
    }
}
