package com.zhi.web.task;

import java.util.Date;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import com.zhi.system.service.BlogMaintenanceState;
import com.zhi.common.utils.ModernDateUtils;
import com.zhi.system.service.IBlogDailyStatsService;
import com.zhi.system.service.IBlogVisitLogService;

/**
 * 每日 PV/UV 统计任务
 *
 * <p>每小时把当日 Redis 计数汇总入 blog_article_daily_stats（保证近实时）；
 * 每天 00:35 汇总前一日最终值并清理前一日 Redis 计数键。</p>
 */
@Component("dailyStatsSyncTask")
public class DailyStatsSyncTask
{
    private static final Logger log = LoggerFactory.getLogger(DailyStatsSyncTask.class);

    @Autowired(required = false)
    private BlogMaintenanceState maintenanceState;

    @Autowired
    private IBlogDailyStatsService blogDailyStatsService;

    @Autowired
    private IBlogVisitLogService blogVisitLogService;

    /**
     * 每小时整点后 20 分：汇总当日
     */
    @Scheduled(cron = "0 20 * * * ?")
    public void syncToday()
    {
        if (maintenanceState != null && maintenanceState.isRestoring())
        {
            return;
        }
        String today = ModernDateUtils.formatNow("yyyyMMdd");
        try
        {
            int handled = blogDailyStatsService.upsertDailyFromRedis(today);
            if (handled > 0)
            {
                log.info("每日 PV/UV 汇总完成（当日）：date={}, articles={}", today, handled);
            }
        }
        catch (Exception e)
        {
            log.error("汇总当日 PV/UV 失败: date={}", today, e);
        }
    }

    /**
     * 每天 00:35：汇总前一日并清理其 Redis 键
     */
    @Scheduled(cron = "0 35 0 * * ?")
    public void finalizeYesterday()
    {
        if (maintenanceState != null && maintenanceState.isRestoring())
        {
            return;
        }
        Date yesterdayDate = ModernDateUtils.toDate(ModernDateUtils.getNowDateTime().minusDays(1));
        String yesterday = ModernDateUtils.format(yesterdayDate, "yyyyMMdd");
        try
        {
            boolean complete = blogDailyStatsService.upsertDailyFromRedisChecked(yesterday);
            if (!complete)
            {
                // 有文章写入失败或 Redis 读取失败：保留昨日全部计数键，等下次重试，绝不能删
                log.warn("前一日 PV/UV 未全部写入，保留 Redis 键待重试：date={}", yesterday);
                return;
            }
            int cleaned = blogDailyStatsService.cleanupDailyRedisKeys(yesterday);
            if (cleaned > 0)
            {
                log.info("前一日 PV/UV 定稿完成：date={}, cleanedKeys={}", yesterday, cleaned);
            }
        }
        catch (Exception e)
        {
            log.error("定稿前一日 PV/UV 失败: date={}", yesterday, e);
        }
    }

    /**
     * 每天 01:10：清理保留期之外的访问明细（默认保留 90 天）
     */
    @Scheduled(cron = "0 10 1 * * ?")
    public void cleanVisitLogs()
    {
        if (maintenanceState != null && maintenanceState.isRestoring())
        {
            return;
        }
        try
        {
            int cleaned = blogVisitLogService.cleanVisitLogs(null);
            if (cleaned > 0)
            {
                log.info("访问明细清理完成：cleaned={}", cleaned);
            }
        }
        catch (Exception e)
        {
            log.error("清理访问明细失败", e);
        }
    }
}
