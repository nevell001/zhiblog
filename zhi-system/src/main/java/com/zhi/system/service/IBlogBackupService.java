package com.zhi.system.service;

import java.util.List;
import org.springframework.core.io.Resource;
import com.zhi.system.domain.BlogBackupFile;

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
     * 创建数据库 + uploadPath 的 zip 备份
     *
     * @return 备份文件信息
     */
    public BlogBackupFile createBackup();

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
}
