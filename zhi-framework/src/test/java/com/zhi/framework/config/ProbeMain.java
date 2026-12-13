package com.zhi.framework.config;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.context.ConfigurableApplicationContext;

/**
 * 子进程入口：启动一个无自动配置的空 Boot 上下文，把关心的属性打到标准输出。
 *
 * <p>由 DotEnvImportTest 以「临时目录为 cwd」拉起，用来复现 {@code ./.env} 按进程工作目录解析的行为。</p>
 */
public final class ProbeMain
{
    private ProbeMain()
    {
    }

    public static void main(String[] args)
    {
        SpringApplication application = new SpringApplication(EmptyConfig.class);
        application.setWebApplicationType(WebApplicationType.NONE);
        application.setLogStartupInfo(false);
        application.setDefaultProperties(java.util.Map.of("spring.config.name", "application"));

        try (ConfigurableApplicationContext context = application.run())
        {
            print(context, "probe.db-host");
            print(context, "probe.db-password");
            print(context, "probe.security-validation");
            print(context, "probe.quoted");
            print(context, "probe.empty");
            print(context, "probe.other");
        }
    }

    /** 空值用 <> 包住，避免和「没有这个键」混淆。 */
    private static void print(ConfigurableApplicationContext context, String key)
    {
        String value = context.getEnvironment().getProperty(key);
        System.out.println(key + "=" + (value == null ? "<null>" : (value.isEmpty() ? "<>" : value)));
    }

    /** 空配置类：不注册任何 bean，只为让 Boot 有起点。 */
    static class EmptyConfig
    {
    }
}
