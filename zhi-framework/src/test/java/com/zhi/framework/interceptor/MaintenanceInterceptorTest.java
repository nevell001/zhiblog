package com.zhi.framework.interceptor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.util.ReflectionTestUtils;

import com.zhi.system.service.BlogMaintenanceState;

class MaintenanceInterceptorTest
{
    @Test
    void blocksWritesDuringRestore() throws Exception
    {
        BlogMaintenanceState state = new BlogMaintenanceState();
        MaintenanceInterceptor interceptor = new MaintenanceInterceptor();
        ReflectionTestUtils.setField(interceptor, "maintenanceState", state);
        state.beginRestore();

        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/system/article");
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertFalse(interceptor.preHandle(request, response, new Object()));
        assertEquals(503, response.getStatus());
        assertTrue(response.getContentAsString().contains("恢复备份"));
    }

    @Test
    void allowsReadsDuringRestore() throws Exception
    {
        BlogMaintenanceState state = new BlogMaintenanceState();
        MaintenanceInterceptor interceptor = new MaintenanceInterceptor();
        ReflectionTestUtils.setField(interceptor, "maintenanceState", state);
        state.beginRestore();

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/system/article/list");
        assertTrue(interceptor.preHandle(request, new MockHttpServletResponse(), new Object()));
    }

    @Test
    void allowsWritesWhenNotRestoring()
    {
        BlogMaintenanceState state = new BlogMaintenanceState();
        MaintenanceInterceptor interceptor = new MaintenanceInterceptor();
        ReflectionTestUtils.setField(interceptor, "maintenanceState", state);

        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/system/article");
        assertTrue(assertDoesNotThrow(() -> interceptor.preHandle(request, new MockHttpServletResponse(), new Object())));
    }

    private boolean assertDoesNotThrow(ThrowingSupplier<Boolean> supplier)
    {
        try
        {
            return supplier.get();
        }
        catch (Exception e)
        {
            throw new AssertionError(e);
        }
    }

    private interface ThrowingSupplier<T>
    {
        T get() throws Exception;
    }
}
