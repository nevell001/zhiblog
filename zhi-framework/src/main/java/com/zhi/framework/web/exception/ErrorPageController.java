package com.zhi.framework.web.exception;

import java.util.LinkedHashMap;
import java.util.Map;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.zhi.common.core.domain.AjaxResult;

/**
 * 错误页出口：把 sendError() 触发的那一类错误还原成真实 HTTP 状态码。
 *
 * <p>为什么需要它：过滤器（防盗链 RefererFilter）、静态资源、Security 前置阶段用
 * {@code sendError(status)} 报错时，请求以 ERROR 分发转入 {@code /error}，此时异常对象已不存在，
 * 全局异常处理器没有第二次机会。项目又把 {@code /error} 交给 Security，一旦被 401 处理器接管，
 * 状态码就会被改写成 HTTP 200。</p>
 *
 * <p>为什么是独立 {@code @RestController}：Spring Boot 会把带 {@code @ControllerAdvice} 的 bean
 * 排除在错误映射之外，放进 GlobalExceptionHandler 里根本不会注册。</p>
 *
 * <p>为什么只做状态码回填、不动异常处理器：控制器层抛出的业务错误继续走
 * 「HTTP 200 + body.code」的 RuoYi 约定，前端 utils/request.ts 依赖 body.code 分发；
 * 只有 sendError 这条路径本来就该是真实状态码，回填它不影响任何前端业务逻辑，
 * 但能让 nginx 访问日志、监控告警与安全扫描看到真相。</p>
 */
@RestController
public class ErrorPageController
{
    /** 兜底状态码：拿不到 ERROR_STATUS_CODE 时按 500 处理，绝不伪装成 200。 */
    private static final int FALLBACK_STATUS = HttpStatus.INTERNAL_SERVER_ERROR.value();

    @RequestMapping("${server.error.path:${error.path:/error}}")
    public ResponseEntity<Map<String, Object>> error(HttpServletRequest request)
    {
        int status = resolveStatus(request);
        AjaxResult body = AjaxResult.error(status, messageFor(status));
        return ResponseEntity.status(status)
                .contentType(MediaType.APPLICATION_JSON)
                .body(new LinkedHashMap<>(body));
    }

    /**
     * 读取容器写入的真实状态码。
     *
     * <p>低于 400 的值一律不采信：错误页被转发时状态码若缺失或被上游改写，
     * 宁可回落成 500 也不能返回「成功」。</p>
     */
    private int resolveStatus(HttpServletRequest request)
    {
        Object attribute = request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE);
        if (attribute instanceof Integer)
        {
            int status = (Integer) attribute;
            return status >= 400 ? status : FALLBACK_STATUS;
        }
        return FALLBACK_STATUS;
    }

    /**
     * 面向客户端的短消息。
     *
     * <p>不复用异常 message：ERROR 分发阶段拿不到原始异常，且任何来自请求的内容
     * 都可能带换行，会污染访问日志。</p>
     */
    private String messageFor(int status)
    {
        switch (status)
        {
            case 400:
                return "请求参数有误";
            case 401:
                return "认证失败，无法访问系统资源";
            case 403:
                return "没有权限访问该资源";
            case 404:
                return "请求的页面或资源不存在";
            case 405:
                return "不支持的请求方式";
            case 413:
                return "上传内容过大";
            case 429:
                return "请求过于频繁，请稍后再试";
            default:
                return status >= 500 ? "服务器内部错误，请联系管理员" : "请求处理失败";
        }
    }
}
