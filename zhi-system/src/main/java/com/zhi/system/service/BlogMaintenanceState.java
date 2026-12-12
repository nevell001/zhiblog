package com.zhi.system.service;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import com.zhi.common.core.redis.RedisCache;

/**
 * 站点维护状态：全站备份恢复期间阻止写请求和定时任务写库。
 *
 * <p>同时保留进程内状态和 Redis 共享键，单机/多实例都能感知恢复状态。
 * Redis 不可用时回退到进程内状态。</p>
 *
 * @author nevell
 */
@Component
public class BlogMaintenanceState
{
    private static final Logger logger = LoggerFactory.getLogger(BlogMaintenanceState.class);
    private static final String REDIS_KEY = "blog:maintenance:restore";
    private static final long TTL_HOURS = 6L;

    private final AtomicBoolean restoring = new AtomicBoolean(false);

    @Autowired(required = false)
    private RedisCache redisCache;

    public boolean isRestoring()
    {
        if (restoring.get())
        {
            return true;
        }
        if (redisCache == null)
        {
            return false;
        }
        try
        {
            return Boolean.TRUE.equals(redisCache.hasKey(REDIS_KEY));
        }
        catch (Exception e)
        {
            logger.warn("读取维护状态失败，回退到进程内状态: {}", e.getMessage());
            return false;
        }
    }

    public void beginRestore()
    {
        restoring.set(true);
        if (redisCache == null)
        {
            return;
        }
        try
        {
            redisCache.setCacheObject(REDIS_KEY, "1", (int) TTL_HOURS, TimeUnit.HOURS);
        }
        catch (Exception e)
        {
            logger.warn("写入共享维护状态失败，仅本实例生效: {}", e.getMessage());
        }
    }

    public void endRestore()
    {
        restoring.set(false);
        if (redisCache == null)
        {
            return;
        }
        try
        {
            redisCache.deleteObject(REDIS_KEY);
        }
        catch (Exception e)
        {
            logger.warn("清理共享维护状态失败: {}", e.getMessage());
        }
    }
}
