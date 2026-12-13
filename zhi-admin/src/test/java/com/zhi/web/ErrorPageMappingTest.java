package com.zhi.web;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.web.servlet.error.ErrorMvcAutoConfiguration;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import com.zhi.RuoYiApplication;
import com.zhi.framework.web.exception.ErrorPageController;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 错误页映射唯一性守卫。
 *
 * <p>回归背景：新增 {@code ErrorPageController} 独占 {@code /error} 后，Spring Boot 的
 * {@code BasicErrorController} 同样映射 {@code /error}，两个方法撞同一路径，应用启动即
 * {@code Ambiguous mapping} 崩溃。当时的单元测试都是 {@code new ErrorPageController()} 直接调用，
 * 没有起 Spring 上下文，所以本地全绿、容器起不来。</p>
 *
 * <p>这里用 {@code WebApplicationContextRunner} 只加载最小的 MVC 上下文，
 * 断言 HandlerMapping 里 {@code /error} 只注册了一次、且来自本项目自己的控制器。</p>
 */
class ErrorPageMappingTest
{
    private final WebApplicationContextRunner runner = new WebApplicationContextRunner()
            .withUserConfiguration(MinimalMvcConfig.class)
            .withPropertyValues("server.error.path=/error");

    @Test
    @DisplayName("排除 ErrorMvcAutoConfiguration 后，/error 只映射一次且来自 ErrorPageController")
    void errorPathIsMappedOnceByProjectController()
    {
        runner.run(context -> {
            // Actuator 也会注册一个子类（controllerEndpointHandlerMapping），按名字取主映射
            RequestMappingHandlerMapping mapping =
                    context.getBean("requestMappingHandlerMapping", RequestMappingHandlerMapping.class);

            long errorMappings = mapping.getHandlerMethods().entrySet().stream()
                    .filter(entry -> entry.getKey().getPatternValues().contains("/error"))
                    .count();

            assertTrue(errorMappings == 1L,
                    "/error 必须且只能有一个映射，实际 " + errorMappings + " 处；多了就是 BasicErrorController 与 ErrorPageController 撞车");

            assertTrue(mapping.getHandlerMethods().values().stream()
                            .anyMatch(info -> info.getBeanType().equals(ErrorPageController.class)),
                    "/error 应交给 ErrorPageController 处理，才能回填真实状态码");
        });
    }

    @Test
    @DisplayName("启动类确实排除了 ErrorMvcAutoConfiguration（否则容器起不来）")
    void applicationExcludesBasicErrorController()
    {
        org.springframework.boot.autoconfigure.SpringBootApplication config =
                RuoYiApplication.class.getAnnotation(org.springframework.boot.autoconfigure.SpringBootApplication.class);

        assertNotNull(config, "RuoYiApplication 应带 @SpringBootApplication");
        assertTrue(java.util.Arrays.asList(config.exclude()).contains(ErrorMvcAutoConfiguration.class),
                "必须排除 ErrorMvcAutoConfiguration，否则 BasicErrorController 会与 ErrorPageController 抢占 /error");
    }

    /** 最小 MVC 配置：只注册控制器与请求映射，不加载数据源、Redis 与安全链。 */
    @Configuration
    @org.springframework.boot.autoconfigure.EnableAutoConfiguration(exclude = {
            org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration.class,
            org.springframework.boot.autoconfigure.jdbc.DataSourceTransactionManagerAutoConfiguration.class,
            org.springframework.boot.autoconfigure.data.redis.RedisAutoConfiguration.class,
            org.springframework.boot.autoconfigure.security.servlet.SecurityAutoConfiguration.class,
            org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration.class,
            org.springframework.boot.actuate.autoconfigure.security.servlet.ManagementWebSecurityAutoConfiguration.class,
            ErrorMvcAutoConfiguration.class})
    @org.springframework.context.annotation.Import({ ErrorPageController.class,
            org.springframework.boot.autoconfigure.web.servlet.WebMvcAutoConfiguration.class })
    static class MinimalMvcConfig
    {
    }
}
