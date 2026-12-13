package com.zhi.framework.web.service;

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
 * 注册链路 user_type 口径守卫（源码级契约，跨模块）。
 *
 * <p>{@code sys_user.user_type} 是前端判定「是否显示管理后台入口」的唯一依据：
 * {@code 00} 系统用户、{@code 01} 博客用户。任何注册入口都必须显式写 {@code 01}，
 * 否则新注册用户会拿到库默认值 {@code 00}，前台把个人中心渲染成管理员界面。
 *
 * <p>历史回归：v1.4.3 之前 {@code insertUser} 漏写 {@code user_type} 列，
 * 存量注册用户因此全部落成系统用户（修复脚本 {@code sql/99_fix_blog_user_type_v1.4.3.sql}）。
 * 持久化本身由 {@code SysUserMapperTest} 覆盖，这里守的是「注册入口有没有设置它」。
 */
class RegisterUserTypePolicyTest
{
    /** 允许出现注册写库的入口类。 */
    private static final List<String> REGISTER_ENTRYPOINTS = List.of(
            "zhi-framework/src/main/java/com/zhi/framework/web/service/SysRegisterService.java",
            "zhi-framework/src/main/java/com/zhi/framework/web/service/BlogUserService.java");

    /**
     * 有意不写 user_type 的入口：后台「新增用户」由管理员创建，
     * 必须落到库默认值 00（系统用户），否则管理员新建的账号看不到后台。
     */
    private static final List<String> INTENTIONAL_SYSTEM_USER_CREATORS = List.of(
            "zhi-admin/src/main/java/com/zhi/web/controller/system/SysUserController.java",
            "zhi-system/src/main/java/com/zhi/system/service/impl/SysUserServiceImpl.java");

    @Test
    @DisplayName("每个注册入口都必须显式设置 user_type 为博客用户 01")
    void everyRegisterEntrypointSetsBlogUserType() throws IOException
    {
        Path root = repoRoot();
        List<String> offenders = new ArrayList<>();

        for (String rel : REGISTER_ENTRYPOINTS)
        {
            Path file = root.resolve(rel);
            assertTrue(Files.exists(file), "注册入口文件不存在：" + rel);

            String source = Files.readString(file);
            boolean setsType = source.contains("setUserType(\"01\")")
                    || source.contains("setUserType(USER_TYPE_BLOG)");
            if (!setsType)
            {
                offenders.add(rel + "  未找到 setUserType(\"01\") / setUserType(USER_TYPE_BLOG)");
            }
        }

        assertTrue(offenders.isEmpty(),
                "以下注册入口没有把新用户标成博客用户，新用户会落到默认的 00（系统用户）：\n"
                        + String.join("\n", offenders));
    }

    @Test
    @DisplayName("BlogUserService 的 USER_TYPE_BLOG 常量必须是 01")
    void blogUserTypeConstantIsOne() throws IOException
    {
        Path root = repoRoot();
        String source = Files.readString(root.resolve(
                "zhi-framework/src/main/java/com/zhi/framework/web/service/BlogUserService.java"));
        assertTrue(source.contains("USER_TYPE_BLOG = \"01\""),
                "USER_TYPE_BLOG 常量已不是 \"01\"，博客用户会被当成系统用户");
    }

    @Test
    @DisplayName("没有其它注册入口绕过这两个类直接 insertUser 而不设 user_type")
    void noOtherRegisterEntrypointBypasses() throws IOException
    {
        Path root = repoRoot();
        List<String> offenders = new ArrayList<>();

        List<Path> scans = List.of(root.resolve("zhi-admin"), root.resolve("zhi-framework"),
                root.resolve("zhi-system"));

        for (Path scanRoot : scans)
        {
            try (Stream<Path> files = Files.walk(scanRoot))
            {
                files.filter(Files::isRegularFile)
                        .filter(p -> p.toString().endsWith(".java"))
                        .filter(p -> !p.toString().contains("/src/test/"))
                        .filter(p -> !p.toString().contains("/mapper/"))
                        .forEach(p -> {
                            String rel = root.relativize(p).toString();
                            if (REGISTER_ENTRYPOINTS.contains(rel)
                                    || INTENTIONAL_SYSTEM_USER_CREATORS.contains(rel))
                            {
                                return;
                            }
                            String src;
                            try
                            {
                                src = Files.readString(p);
                            }
                            catch (IOException e)
                            {
                                return;
                            }
                            // 直接调 insertUser 的地方（用户管理的新增用户除外，它有意落 00）
                            if (src.contains(".insertUser("))
                            {
                                offenders.add(rel);
                            }
                        });
            }
        }

        assertTrue(offenders.isEmpty(),
                "以下类直接调用 insertUser，请确认已显式设置 user_type，或加入本守卫的白名单：\n"
                        + String.join("\n", offenders));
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
