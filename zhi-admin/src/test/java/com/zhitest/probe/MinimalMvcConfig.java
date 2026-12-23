package com.zhitest.probe;

import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.DataSourceTransactionManagerAutoConfiguration;
import org.springframework.boot.autoconfigure.data.redis.RedisAutoConfiguration;
import org.springframework.boot.autoconfigure.security.servlet.SecurityAutoConfiguration;
import org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration;
import org.springframework.boot.autoconfigure.web.servlet.WebMvcAutoConfiguration;
import org.springframework.boot.autoconfigure.web.servlet.error.ErrorMvcAutoConfiguration;
import org.springframework.boot.actuate.autoconfigure.security.servlet.ManagementWebSecurityAutoConfiguration;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

import com.zhi.framework.web.exception.ErrorPageController;

/**
 * ErrorPageMappingTest 的最小 MVC 配置。
 *
 * <p>刻意放在 {@code com.zhi} 之外：{@code @SpringBootTest} 的组件扫描会扫 {@code com.zhi} 下的
 * 所有测试类，若把这个带 {@code @EnableAutoConfiguration(exclude=…)} 的类放进去，会连
 * SecurityAutoConfiguration 一起排除，把真正的启动上下文弄坏（表现为缺 HttpSecurity）。</p>
 */
@Configuration
@EnableAutoConfiguration(exclude = {
        DataSourceAutoConfiguration.class,
        DataSourceTransactionManagerAutoConfiguration.class,
        RedisAutoConfiguration.class,
        SecurityAutoConfiguration.class,
        UserDetailsServiceAutoConfiguration.class,
        ManagementWebSecurityAutoConfiguration.class,
        ErrorMvcAutoConfiguration.class })
@Import({ ErrorPageController.class, WebMvcAutoConfiguration.class })
public class MinimalMvcConfig
{
}
