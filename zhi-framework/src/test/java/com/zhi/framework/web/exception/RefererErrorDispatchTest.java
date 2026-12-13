package com.zhi.framework.web.exception;

import jakarta.servlet.DispatcherType;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import com.zhi.common.filter.RefererFilter;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 端到端校验：防盗链 sendError(403) 在被 /error 接管后仍是真实状态码。
 *
 * <p>不起完整 Spring 上下文（仓库里目前没有 @SpringBootTest），而是按生产接线
 * 手工串起 RefererFilter → ERROR 分发 → ErrorPageController，验证状态码在整条链路上不丢。</p>
 */
class RefererErrorDispatchTest
{
    @Test
    @DisplayName("恶意 Referer 触发的 403 经过 ERROR 分发后仍是 403")
    void hotLinkRejectionKeepsForbiddenStatus() throws Exception
    {
        RefererFilter filter = new RefererFilter(() -> true, () -> List.of("zhiblog.com"));

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/profile/a.png");
        request.setServerName("zhiblog.com");
        request.addHeader("Referer", "https://evil.example/hotlink");
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicBoolean chainContinued = new AtomicBoolean(false);

        filter.doFilter(request, response, (req, res) -> chainContinued.set(true));

        assertTrue(!chainContinued.get(), "防盗链未命中白名单时不得放行到下游");
        assertEquals(403, response.getStatus(), "过滤器层 sendError 应保持 403");

        // 容器把 sendError 转成 ERROR 分发：状态码以请求属性交棒给 /error
        MockHttpServletRequest errorRequest = new MockHttpServletRequest("GET", "/error");
        errorRequest.setDispatcherType(DispatcherType.ERROR);
        errorRequest.setAttribute(jakarta.servlet.RequestDispatcher.ERROR_REQUEST_URI, "/profile/a.png");
        errorRequest.setAttribute(jakarta.servlet.RequestDispatcher.ERROR_STATUS_CODE, response.getStatus());

        var rendered = new ErrorPageController().error(errorRequest);

        assertEquals(403, rendered.getStatusCode().value(), "错误页必须回填真实状态码");
        assertEquals(403, rendered.getBody().get("code"), "body.code 必须与状态码一致");
    }

    @Test
    @DisplayName("同源请求正常放行，不产生错误响应")
    void sameOriginIsAllowed() throws Exception
    {
        RefererFilter filter = new RefererFilter(() -> true, () -> List.of("zhiblog.com"));

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/profile/a.png");
        request.setServerName("zhiblog.com");
        request.addHeader("Referer", "https://zhiblog.com/blog/article/1");
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicBoolean chainContinued = new AtomicBoolean(false);

        filter.doFilter(request, response, (req, res) -> chainContinued.set(true));

        assertTrue(chainContinued.get(), "同源 Referer 必须放行");
        assertEquals(200, response.getStatus());
    }
}
