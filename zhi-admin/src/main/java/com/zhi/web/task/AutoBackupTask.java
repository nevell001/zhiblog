package com.zhi.web.task;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.zhi.system.service.IBlogBackupService;

/**
 * 每日自动备份与旧自动备份清理。
 *
 * <p>默认关闭，需在 application.yml 或环境变量中设置
 * {@code blog.backup.enabled=true} 后启用。</p>
 *
 * @author nevell
 */
@Component
@ConditionalOnProperty(prefix = "blog.backup", name = "enabled", havingValue = "true")
public class AutoBackupTask
{
    private static final Logger logger = LoggerFactory.getLogger(AutoBackupTask.class);

    private static final String AUTO_BACKUP_PREFIX = "zhiblog-auto-";

    @Autowired
    private IBlogBackupService blogBackupService;

    @Value("${blog.backup.auto-keep:7}")
    private int autoKeep;

    @Value("${blog.backup.manual-keep:0}")
    private int manualKeep;

    @Scheduled(cron = "${blog.backup.cron:0 30 3 * * ?}")
    public void createAutoBackup()
    {
        try
        {
            blogBackupService.createBackupAsync(AUTO_BACKUP_PREFIX);
            logger.info("已提交每日自动备份任务");
        }
        catch (Exception e)
        {
            logger.warn("提交每日自动备份失败: {}", e.getMessage());
        }
    }

    @Scheduled(cron = "${blog.backup.cleanup-cron:0 0 4 * * ?}")
    public void cleanupAutoBackups()
    {
        try
        {
            blogBackupService.pruneAutoBackups(autoKeep);
            blogBackupService.pruneManualBackups(manualKeep);
        }
        catch (Exception e)
        {
            logger.warn("清理旧自动备份失败: {}", e.getMessage());
        }
    }
}
