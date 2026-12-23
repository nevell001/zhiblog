package com.zhi.web;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import com.zhi.common.cache.UnifiedCacheManager;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.test.context.ActiveProfiles;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 启动级冒烟：真正把 Spring 上下文拉起来（随机端口 + 真 Servlet 容器），而不是只调用控制器方法。
 *
 * <p>为什么要有这个：{@code ErrorPageController} 与 {@code BasicErrorController} 抢 {@code /error}
 * 映射的那次事故，单测全绿、容器起不来——因为所有单测都是 {@code new Controller()} 直接调方法，
 * 从来没让 Spring 解析过配置和 Bean。这条测试就是补这个洞。</p>
 *
 * <p>测试数据用 H2 内存库（只建启动阶段会读到的 4 张表），并通过 @MockBean 模拟缓存管理器，
 * 不依赖外部 MySQL / Redis。</p>
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.druid.master.url=jdbc:h2:mem:smoke;MODE=MySQL;DB_CLOSE_DELAY=-1;INIT=RUNSCRIPT FROM 'classpath:smoke-schema.sql'",
        "spring.datasource.druid.master.username=sa",
        "spring.datasource.druid.master.password=",
        "spring.datasource.druid.master.driverClassName=org.h2.Driver",
        "spring.datasource.druid.master.initial-size=1",
        "spring.datasource.druid.master.min-idle=1",
        "spring.datasource.druid.master.max-active=5"
})
@ActiveProfiles("test")
class SmokeApplicationTest
{
    @Autowired
    private TestRestTemplate rest;

    @MockBean
    private UnifiedCacheManager unifiedCacheManager;

    @Test
    @DisplayName("上下文能启动，/system/version 返回当前版本")
    void systemVersionAnswersFromRealContext()
    {
        var response = rest.getForEntity("/system/version", String.class);

        assertEquals(200, response.getStatusCode().value());
        assertTrue(response.getBody() != null && response.getBody().contains("\"version\""),
                "版本接口应返回 version 字段，实际：" + response.getBody());
    }

    @Test
    @DisplayName("/error 由 ErrorPageController 独占，直接访问回落到 500 而不是 404/歧义")
    void errorEndpointIsMappedByProjectController()
    {
        var response = rest.getForEntity("/error", String.class);

        assertEquals(500, response.getStatusCode().value());
        assertTrue(response.getBody() != null && response.getBody().contains("\"code\":500"),
                "错误页 body 应为 AjaxResult code=500，实际：" + response.getBody());
    }

    @Test
    @DisplayName("不存在的静态资源返回真实 HTTP 404")
    void missingStaticResourceAnswers404()
    {
        var response = rest.getForEntity("/profile/smoke-missing.png", String.class);

        assertEquals(404, response.getStatusCode().value());
        assertTrue(response.getBody() != null && response.getBody().contains("\"code\":404"),
                "body.code 应与 HTTP 状态码一致，实际：" + response.getBody());
    }
}
