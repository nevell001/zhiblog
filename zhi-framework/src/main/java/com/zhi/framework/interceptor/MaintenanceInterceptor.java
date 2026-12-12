package com.zhi.framework.interceptor;

import java.io.IOException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import com.zhi.system.service.BlogMaintenanceState;

/**
 * 备份恢复期间阻止写请求，避免恢复过程中产生新数据。
 *
 * @author nevell
 */
@Component
public class MaintenanceInterceptor implements HandlerInterceptor
{
    @Autowired(required = false)
    private BlogMaintenanceState maintenanceState;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
        throws IOException
    {
        if (maintenanceState == null || !maintenanceState.isRestoring())
        {
            return true;
        }
        String method = request.getMethod();
        if ("GET".equalsIgnoreCase(method) || "HEAD".equalsIgnoreCase(method)
            || "OPTIONS".equalsIgnoreCase(method))
        {
            return true;
        }
        response.setStatus(HttpServletResponse.SC_SERVICE_UNAVAILABLE);
        response.setCharacterEncoding("UTF-8");
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write("{\"code\":503,\"msg\":\"系统正在恢复备份，请稍后重试\"}");
        return false;
    }
}
