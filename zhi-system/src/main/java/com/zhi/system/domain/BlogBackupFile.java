package com.zhi.system.domain;

/**
 * 备份文件信息（不落库，按备份目录实时扫描）
 *
 * @author nevell
 */
public class BlogBackupFile
{
    /** 文件名 */
    private String name;

    /** 文件大小（字节） */
    private Long size;

    /** 最后修改时间戳 */
    private Long lastModified;

    public BlogBackupFile()
    {
    }

    public BlogBackupFile(String name, Long size, Long lastModified)
    {
        this.name = name;
        this.size = size;
        this.lastModified = lastModified;
    }

    public String getName()
    {
        return name;
    }

    public void setName(String name)
    {
        this.name = name;
    }

    public Long getSize()
    {
        return size;
    }

    public void setSize(Long size)
    {
        this.size = size;
    }

    public Long getLastModified()
    {
        return lastModified;
    }

    public void setLastModified(Long lastModified)
    {
        this.lastModified = lastModified;
    }
}
