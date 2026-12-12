package com.zhi.system.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.zhi.common.core.redis.RedisCache;

@ExtendWith(MockitoExtension.class)
class BlogMaintenanceStateTest
{
    @Mock
    private RedisCache redisCache;

    @InjectMocks
    private BlogMaintenanceState state;

    @Test
    void readsSharedMaintenanceKeyFromRedis()
    {
        when(redisCache.hasKey("blog:maintenance:restore")).thenReturn(true);
        assertTrue(state.isRestoring());
    }

    @Test
    void beginAndEndWriteSharedKey()
    {
        state.beginRestore();
        assertTrue(state.isRestoring());
        verify(redisCache).setCacheObject("blog:maintenance:restore", "1", 6, TimeUnit.HOURS);

        state.endRestore();
        assertFalse(state.isRestoring());
        verify(redisCache).deleteObject("blog:maintenance:restore");
    }
}
