package com.zhi.system.service;

import java.util.List;
import org.springframework.core.io.Resource;
import com.zhi.system.domain.BlogBackupFile;
import com.zhi.system.domain.BlogBackupTask;

/**
 * 全站备份/恢复Service接口
 *
 * @author nevell
 */
public interface IBlogBackupService
{
    /**
     * 列出备份文件
     *
     * @return 备份文件列表
     */
    public List<BlogBackupFile> listBackups();

    /**
     * 创建数据库 + uploadPath 的 zip 备份（同步，供内部/测试使用）
     *
     * @return 备份文件信息
     */
    public BlogBackupFile createBackup();

    /**
     * 异步创建备份，立即返回任务状态
     *
     * @return 备份任务
     */
    public BlogBackupTask createBackupAsync();

    /**
     * 异步创建备份，可指定文件名前缀（用于区分自动/手动备份）
     *
     * @param namePrefix 文件名前缀
     * @return 备份任务
     */
    public BlogBackupTask createBackupAsync(String namePrefix);

    /**
     * 清理旧的自动备份，只保留最近 keep 份
     *
     * @param keep 保留数量
     * @return 删除的文件数量
     */
    public int pruneAutoBackups(int keep);

    /**
     * 清理旧的手动备份；keep <= 0 表示不自动清理
     *
     * @param keep 保留数量
     * @return 删除的文件数量
     */
    public int pruneManualBackups(int keep);

    /**
     * 查询备份任务状态
     *
     * @param taskId 任务ID
     * @return 任务状态，不存在时返回 null
     */
    public BlogBackupTask getBackupTask(String taskId);

    /**
     * 读取备份文件用于下载
     *
     * @param fileName 文件名
     * @return 文件资源
     */
    public Resource loadBackup(String fileName);

    /**
     * 删除备份文件
     *
     * @param fileName 文件名
     * @return 结果
     */
    public boolean deleteBackup(String fileName);

    /**
     * 从备份恢复数据库与上传文件
     *
     * @param fileName 文件名
     * @param confirm  必须为 RESTORE
     */
    public void restoreBackup(String fileName, String confirm);

    /**
     * 异步恢复备份，立即返回任务状态，前端轮询进度
     *
     * @param fileName 备份文件名
     * @param confirm  必须为 RESTORE
     * @return 恢复任务
     */
    public BlogBackupTask restoreBackupAsync(String fileName, String confirm);
}
