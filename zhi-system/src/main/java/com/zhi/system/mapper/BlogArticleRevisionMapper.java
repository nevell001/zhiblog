package com.zhi.system.mapper;

import java.util.List;
import org.apache.ibatis.annotations.Param;
import com.zhi.system.domain.BlogArticleRevision;

/**
 * 博客文章版本快照Mapper
 *
 * @author nevell
 */
public interface BlogArticleRevisionMapper
{
    /**
     * 查询某篇文章的版本列表（不含正文）
     *
     * @param articleId 文章ID
     * @return 版本列表
     */
    public List<BlogArticleRevision> selectRevisionsByArticleId(Long articleId);

    /**
     * 查询版本详情（含正文）
     *
     * @param id 版本ID
     * @return 版本详情
     */
    public BlogArticleRevision selectRevisionById(Long id);

    /**
     * 查询文章当前最大版本号
     *
     * @param articleId 文章ID
     * @return 最大版本号，无版本时为 null
     */
    public Integer selectMaxVersionNo(Long articleId);

    /**
     * 新增版本快照
     *
     * @param revision 版本快照
     * @return 结果
     */
    public int insertRevision(BlogArticleRevision revision);

    /**
     * 按文章ID批量删除版本快照
     *
     * @param articleIds 文章ID数组
     * @return 结果
     */
    public int deleteRevisionsByArticleIds(Long[] articleIds);

    /**
     * 删除指定版本号及之前的旧版本（用于按篇保留最近 N 个版本）
     *
     * @param articleId 文章ID
     * @param versionNo 版本号上限（包含）
     * @return 结果
     */
    public int deleteRevisionsUpToVersion(@Param("articleId") Long articleId,
        @Param("versionNo") Integer versionNo);

    /**
     * 回填文章最新版本的标签快照
     *
     * @param articleId 文章ID
     * @param tagIds 逗号分隔的标签ID
     * @return 结果
     */
    public int updateLatestRevisionTagIds(@Param("articleId") Long articleId,
        @Param("tagIds") String tagIds);
}
