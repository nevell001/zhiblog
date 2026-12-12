package com.zhi.system.service;

import java.util.List;
import java.util.Map;
import com.zhi.system.domain.BlogArticle;
import com.zhi.system.domain.BlogArticleRevision;

/**
 * 博客文章Service接口
 * 
 * @author nevell
 * @date 2025-07-18
 */
public interface IBlogArticleService 
{
    /**
     * 查询博客文章
     * 
     * @param id 博客文章主键
     * @return 博客文章
     */
    public BlogArticle selectBlogArticleById(Long id);

    /**
     * 查询某篇文章的版本列表（不含正文）
     *
     * @param articleId 文章ID
     * @return 版本列表
     */
    public List<BlogArticleRevision> selectArticleRevisions(Long articleId);

    /**
     * 查询版本详情（含正文）
     *
     * @param revisionId 版本ID
     * @return 版本详情
     */
    public BlogArticleRevision selectArticleRevision(Long revisionId);

    /**
     * 将文章内容恢复到指定历史版本；不改变当前发布状态
     *
     * @param revisionId 版本ID
     * @return 结果
     */
    public int restoreArticleRevision(Long revisionId);

    /**
     * 标签关联更新后，回填最新版本快照的标签，避免快照记录旧标签
     *
     * @param articleId 文章ID
     */
    public void refreshLatestRevisionTags(Long articleId);

    /**
     * 查询博客文章列表
     * 
     * @param blogArticle 博客文章
     * @return 博客文章集合
     */
    public List<BlogArticle> selectBlogArticleList(BlogArticle blogArticle);

    /**
     * 站点地图专用列表（只含 id 与更新时间）
     *
     * @return 文章集合
     */
    public List<BlogArticle> selectSitemapArticles();

    /**
     * 导出专用列表（含正文）
     *
     * @param blogArticle 查询条件
     * @return 文章集合
     */
    public List<BlogArticle> selectBlogArticleListForExport(BlogArticle blogArticle);

    /**
     * 查询博客文章列表（带缓存）
     * 
     * @param blogArticle 博客文章
     * @return 博客文章集合
     */
    public List<BlogArticle> selectBlogArticleListWithCache(BlogArticle blogArticle);

    /**
     * 新增博客文章
     * 
     * @param blogArticle 博客文章
     * @return 结果
     */
    public int insertBlogArticle(BlogArticle blogArticle);

    /**
     * 修改博客文章
     * 
     * @param blogArticle 博客文章
     * @return 结果
     */
    public int updateBlogArticle(BlogArticle blogArticle);

    /**
     * 批量删除博客文章（移入回收站，可从回收站恢复）
     * 
     * @param ids 需要删除的博客文章主键
     * @return 结果
     */
    public int deleteBlogArticleByIds(Long[] ids);

    /**
     * 删除博客文章信息（移入回收站，可从回收站恢复）
     * 
     * @param id 博客文章主键
     * @return 结果
     */
    public int deleteBlogArticleById(Long id);

    /**
     * 从回收站恢复文章；回收站期间标题可能已被占用，冲突时拒绝恢复
     *
     * @param ids 文章ID集合
     * @return 结果
     */
    public int restoreBlogArticleByIds(Long[] ids);

    /**
     * 从回收站彻底删除文章（物理删除，不可恢复）
     *
     * @param ids 文章ID集合
     * @return 结果
     */
    public int deleteRecycleBinByIds(Long[] ids);

    /**
     * 清理回收站中超过保留期的文章（定时任务调用）
     *
     * @param retentionDays 保留天数，null 或小于 1 时使用默认值
     * @return 彻底删除的文章数量
     */
    public int cleanRecycleBin(Integer retentionDays);

    /**
     * 增加文章浏览量（无去重，兼容旧调用）
     * 
     * @param id 文章ID
     */
    public void addViewCount(Long id);

    /**
     * 增加文章浏览量（按访问者去重）
     *
     * @param id 文章ID
     * @param viewerKey 访问者标识（用户ID 或 IP），同一访问者 24 小时内只计一次；
     *                  传 null 时不进行去重
     */
    public void addViewCount(Long id, String viewerKey);

    /**
     * 根据标签ID查询文章列表
     * 
     * @param tagId 标签ID
     * @return 文章列表
     */
    public List<BlogArticle> selectArticlesByTagId(Long tagId);

    /**
     * 获取上一篇文章
     * 
     * @param id 当前文章ID
     * @return 上一篇文章
     */
    public BlogArticle getPrevArticle(Long id);

    /**
     * 获取下一篇文章
     * 
     * @param id 当前文章ID
     * @return 下一篇文章
     */
    public BlogArticle getNextArticle(Long id);

    /**
     * 获取文章归档（按年月分组）
     * 
     * @return 归档列表
     */
    public List<Map<String, Object>> getArticleArchive();

    /**
     * 获取指定年份的文章日历（按天聚合）
     *
     * @param year 年份
     * @return 年-月-日与文章数
     */
    public List<Map<String, Object>> getArticleCalendar(Integer year);

    /**
     * 搜索文章（根据标题和内容搜索）
     * 
     * @param keyword 搜索关键词
     * @param blogArticle 查询条件
     * @return 文章列表
     */
    public List<BlogArticle> searchArticles(String keyword, BlogArticle blogArticle);

    /**
     * 插入文章标签关联关系
     *
     * @param articleId 文章ID
     * @param tagIds 标签ID列表
     * @return 结果
     */
    public int insertArticleTagRelations(Long articleId, List<Long> tagIds);

    /**
     * 更新文章标签关联关系
     *
     * @param articleId 文章ID
     * @param tagIds 标签ID列表
     * @return 结果
     */
    public int updateArticleTagRelations(Long articleId, List<Long> tagIds);

    /**
     * 删除文章标签关联关系
     *
     * @param articleId 文章ID
     * @return 结果
     */
    public int deleteArticleTagRelations(Long articleId);

    /**
     * 批量更新文章状态
     *
     * @param ids 文章ID列表
     * @param status 状态
     * @return 结果
     */
    public int updateArticleStatus(List<Long> ids, Integer status);

    /**
     * 查询博客文章数量
     * 
     * @param blogArticle 查询条件
     * @return 文章数量
     */
    public Long selectBlogArticleCount(BlogArticle blogArticle);

    /**
     * 获取文章总浏览量
     * 
     * @return 总浏览量
     */
    public Long selectTotalViewCount();

    /**
     * 获取文章平均浏览量
     *
     * @return 平均浏览量
     */
    public Double selectAverageViewCount();

    /**
     * 获取文章发布趋势（按月统计）
     *
     * @return 文章发布趋势数据
     */
    public List<Map<String, Object>> selectArticleTrend();

    /**
     * 获取热门文章（按浏览量降序排序）
     *
     * @param blogArticle 查询条件
     * @return 热门文章列表
     */
    public List<BlogArticle> selectHotArticles(BlogArticle blogArticle);

    /**
     * 根据归档月份获取文章列表
     *
     * @param blogArticle 查询条件（包含archiveDate）
     * @return 文章列表
     */
    public List<BlogArticle> selectArticlesByArchive(BlogArticle blogArticle);

    /**
     * 批量更新文章置顶状态
     *
     * @param ids 文章ID列表
     * @param isTop 置顶状态（0-不置顶，1-置顶）
     * @return 结果
     */
    public int updateArticleTopStatus(List<Long> ids, Integer isTop);

    /**
     * 批量更新文章推荐状态
     *
     * @param ids 文章ID列表
     * @param isRecommend 推荐状态（0-不推荐，1-推荐）
     * @return 结果
     */
    public int updateArticleRecommendStatus(List<Long> ids, Integer isRecommend);

    /**
     * 获取相关文章（基于相同分类或标签）
     *
     * @param id 当前文章ID
     * @return 相关文章列表
     */
    public List<BlogArticle> selectRelatedArticles(Long id);

    /**
     * 定时发布：将已到发布时间的定时文章（status=2）置为已发布
     *
     * @return 发布的文章数量
     */
    public int publishScheduledArticles();
}