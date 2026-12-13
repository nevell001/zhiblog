package com.zhi.framework.web.exception;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.lang.reflect.Method;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 404 异常必须被专属分支接住，而不是落进 {@code Exception} 兜底。
 *
 * <p>回归背景：Spring 6 把「静态资源不存在」抛成 {@link NoResourceFoundException}，它继承
 * {@code ServletException} 而非运行时异常。若全局处理器没有为它专门写分支，它会被
 * {@code @ExceptionHandler(Exception.class)} 那条兜底吃掉，返回 {@code HTTP 200 + code 500}，
 * nginx、监控与安全扫描都看不到 404。</p>
 *
 * <p>为什么用注解断言而不是发请求：在最小 MVC 上下文里静态资源解析行为与完整应用不同，
 * 断「异常是否被正确路由」比断一次真实请求更稳，也更直接地守住这条根因。</p>
 */
class NoResourceFoundHandlingTest
{
    @Test
    @DisplayName("NoResourceFoundException 有专属的 @ExceptionHandler，不会落进 Exception 兜底")
    void noResourceFoundHasDedicatedHandler() throws Exception
    {
        boolean dedicated = Arrays.stream(GlobalExceptionHandler.class.getDeclaredMethods())
                .map(this::exceptionTypes)
                .anyMatch(types -> types.contains(NoResourceFoundException.class));

        assertTrue(dedicated,
                "必须在 GlobalExceptionHandler 里为 NoResourceFoundException 写分支，"
                        + "否则静态资源 404 会被 Exception 兜底改写成 HTTP 200 + code 500");
    }

    @Test
    @DisplayName("兜底分支不得声明为 Exception 优先于 NoResourceFoundException 专属分支")
    void fallbackHandlerDoesNotClaimNoResourceFound() throws Exception
    {
        Method fallback = Arrays.stream(GlobalExceptionHandler.class.getDeclaredMethods())
                .filter(m -> exceptionTypes(m).contains(Exception.class))
                .findFirst()
                .orElseThrow(() -> new AssertionError("缺少 Exception 兜底分支"));

        assertTrue(exceptionTypes(fallback).size() == 1,
                "兜底分支只应声明 Exception.class，不要把其它异常塞进去，否则子类的专属分支会被抢走");
    }

    private java.util.List<Class<? extends Throwable>> exceptionTypes(Method method) {
        ExceptionHandler annotation = AnnotatedElementUtils.findMergedAnnotation(method, ExceptionHandler.class);
        return annotation == null ? java.util.List.of() : Arrays.asList(annotation.value());
    }
}
