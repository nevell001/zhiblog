package com.zhi.system.domain;

import java.util.Date;

/**
 * 全站备份异步任务状态
 *
 * @author nevell
 */
public class BlogBackupTask
{
    public static final String PENDING = "PENDING";
    public static final String RUNNING = "RUNNING";
    public static final String SUCCESS = "SUCCESS";
    public static final String FAILED = "FAILED";

    /** 任务ID */
    private String id;

    /** 状态 PENDING/RUNNING/SUCCESS/FAILED */
    private volatile String status;

    /** 进度 0-100 */
    private volatile Integer progress;

    /** 当前阶段说明或失败原因 */
    private volatile String message;

    /** 成功后的备份文件名 */
    private volatile String fileName;

    /** 创建时间 */
    private Date createTime;

    /** 完成时间 */
    private Date finishTime;

    /** 最后更新时间，用于持久化任务的超时判断 */
    private volatile Date lastUpdateTime;

    /** 创建该任务的应用实例ID，用于重启后识别遗留任务 */
    private String instanceId;

    public BlogBackupTask()
    {
    }

    public BlogBackupTask(String id, String status, Integer progress, String message)
    {
        this.id = id;
        this.status = status;
        this.progress = progress;
        this.message = message;
        this.createTime = new Date();
        this.lastUpdateTime = this.createTime;
    }

    public String getId()
    {
        return id;
    }

    public void setId(String id)
    {
        this.id = id;
    }

    public String getStatus()
    {
        return status;
    }

    public void setStatus(String status)
    {
        this.status = status;
    }

    public Integer getProgress()
    {
        return progress;
    }

    public void setProgress(Integer progress)
    {
        this.progress = progress;
    }

    public String getMessage()
    {
        return message;
    }

    public void setMessage(String message)
    {
        this.message = message;
    }

    public String getFileName()
    {
        return fileName;
    }

    public void setFileName(String fileName)
    {
        this.fileName = fileName;
    }

    public Date getCreateTime()
    {
        return createTime;
    }

    public void setCreateTime(Date createTime)
    {
        this.createTime = createTime;
    }

    public String getInstanceId()
    {
        return instanceId;
    }

    public void setInstanceId(String instanceId)
    {
        this.instanceId = instanceId;
    }

    public Date getLastUpdateTime()
    {
        return lastUpdateTime;
    }

    public void setLastUpdateTime(Date lastUpdateTime)
    {
        this.lastUpdateTime = lastUpdateTime;
    }

    public Date getFinishTime()
    {
        return finishTime;
    }

    public void setFinishTime(Date finishTime)
    {
        this.finishTime = finishTime;
    }
}
