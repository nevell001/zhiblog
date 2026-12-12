package com.zhi.system.domain;

import com.zhi.common.core.domain.BaseEntity;

/**
 * 博客文章版本快照对象 blog_article_revision
 *
 * @author nevell
 */
public class BlogArticleRevision extends BaseEntity
{
    private static final long serialVersionUID = 1L;

    /** 版本ID */
    private Long id;

    /** 文章ID */
    private Long articleId;

    /** 版本号，同一文章内递增 */
    private Integer versionNo;

    /** 文章标题快照 */
    private String title;

    /** 摘要快照 */
    private String summary;

    /** HTML 正文快照 */
    private String content;

    /** Markdown 源码快照 */
    private String contentMd;

    /** 封面图快照 */
    private String coverUrl;

    /** 分类ID快照 */
    private Long categoryId;

    /** 内容格式 html|markdown */
    private String format;

    /** 文章状态快照 */
    private Long status;

    /** 标签ID快照，逗号分隔；null 表示旧版本未记录标签 */
    private String tagIds;

    /** 变更类型 create|update|restore */
    private String changeType;

    public Long getId()
    {
        return id;
    }

    public void setId(Long id)
    {
        this.id = id;
    }

    public Long getArticleId()
    {
        return articleId;
    }

    public void setArticleId(Long articleId)
    {
        this.articleId = articleId;
    }

    public Integer getVersionNo()
    {
        return versionNo;
    }

    public void setVersionNo(Integer versionNo)
    {
        this.versionNo = versionNo;
    }

    public String getTitle()
    {
        return title;
    }

    public void setTitle(String title)
    {
        this.title = title;
    }

    public String getSummary()
    {
        return summary;
    }

    public void setSummary(String summary)
    {
        this.summary = summary;
    }

    public String getContent()
    {
        return content;
    }

    public void setContent(String content)
    {
        this.content = content;
    }

    public String getContentMd()
    {
        return contentMd;
    }

    public void setContentMd(String contentMd)
    {
        this.contentMd = contentMd;
    }

    public String getCoverUrl()
    {
        return coverUrl;
    }

    public void setCoverUrl(String coverUrl)
    {
        this.coverUrl = coverUrl;
    }

    public Long getCategoryId()
    {
        return categoryId;
    }

    public void setCategoryId(Long categoryId)
    {
        this.categoryId = categoryId;
    }

    public String getFormat()
    {
        return format;
    }

    public void setFormat(String format)
    {
        this.format = format;
    }

    public Long getStatus()
    {
        return status;
    }

    public void setStatus(Long status)
    {
        this.status = status;
    }

    public String getTagIds()
    {
        return tagIds;
    }

    public void setTagIds(String tagIds)
    {
        this.tagIds = tagIds;
    }

    public String getChangeType()
    {
        return changeType;
    }

    public void setChangeType(String changeType)
    {
        this.changeType = changeType;
    }
}
