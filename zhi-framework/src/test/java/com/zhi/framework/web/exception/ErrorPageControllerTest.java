package com.zhi.framework.web.exception;

import java.util.Map;

import jakarta.servlet.RequestDispatcher;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.http.ResponseEntity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

/**
 * 错误页状态码回填契约。
 *
 * <p>回归背景：防盗链 RefererFilter 用 sendError(403) 报错，ERROR 分发转入 /error 后
 * 若被 Security 的 401 处理器接管，状态码会被改写成 HTTP 200，nginx 与监控看不到错误。</p>
 */
class ErrorPageControllerTest
{
    private final ErrorPageController controller = new ErrorPageController();

    @Test
    @DisplayName("防盗链等 sendError 场景回填真实状态码，body.code 与之一致")
    void sendErrorStatusIsRestored()
    {
        for (int status : new int[] { 403, 404, 405, 413, 429, 500, 503 })
        {
            MockHttpServletRequest request = new MockHttpServletRequest();
            request.setAttribute(RequestDispatcher.ERROR_STATUS_CODE, status);

            ResponseEntity<Map<String, Object>> response = controller.error(request);

            assertEquals(status, response.getStatusCode().value(), "HTTP 状态码必须是容器给的真实值");
            assertEquals(status, response.getBody().get("code"), "body.code 必须与 HTTP 状态码一致");
            assertNotEquals(200, response.getStatusCode().value(), "错误响应不得伪装成 200");
        }
    }

    @Test
    @DisplayName("拿不到状态码时回落 500，绝不返回 200")
    void missingStatusFallsBackToServerError()
    {
        ResponseEntity<Map<String, Object>> response = controller.error(new MockHttpServletRequest());

        assertEquals(500, response.getStatusCode().value());
        assertEquals(500, response.getBody().get("code"));
    }

    @Test
    @DisplayName("低于 400 的状态码同样回落 500，避免错误页被改写成成功")
    void successStatusIsNotTrusted()
    {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute(RequestDispatcher.ERROR_STATUS_CODE, 200);

        assertEquals(500, controller.error(request).getStatusCode().value());
    }

    @Test
    @DisplayName("响应体只带 code/msg，不回显请求内容，避免日志注入")
    void bodyDoesNotEchoRequest()
    {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute(RequestDispatcher.ERROR_STATUS_CODE, 403);
        request.addHeader("Referer", "https://evil.example/\nINJECTED");

        Map<String, Object> body = controller.error(request).getBody();

        assertEquals(2, body.size(), "错误体应只有 code 与 msg 两个字段");
        assertEquals(Boolean.FALSE, body.containsKey("path"), "不得回显请求路径");
        assertEquals(Boolean.FALSE, body.toString().contains("INJECTED"), "不得回显请求头");
    }
}
