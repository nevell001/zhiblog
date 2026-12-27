package com.zhi.system.mapper;

import java.util.List;
import org.apache.ibatis.annotations.Param;
import com.zhi.system.domain.BlogComment;

/**
 * 博客评论Mapper接口
 * 
 * @author nevell
 */
public interface BlogCommentMapper
{
    /**
     * 查询博客评论
     * 
     * @param id 博客评论主键
     * @return 博客评论
     */
    public BlogComment selectBlogCommentById(Long id);

    /**
     * 查询博客评论列表
     * 
     * @param blogComment 博客评论
     * @return 博客评论集合
     */
    public List<BlogComment> selectBlogCommentList(BlogComment blogComment);

    /**
     * 查询前台公开评论列表（不含 email 等 PII）
     *
     * @param blogComment 评论查询条件
     * @return 评论集合
     */
    public List<BlogComment> selectFrontCommentList(BlogComment blogComment);

    /**
     * 只取当前页顶级评论线程下的全部已发布回复（含楼中楼），避免每页加载整篇文章的回复
     *
     * @param articleId 文章ID
     * @param rootIds 当前页顶级评论ID
     * @return 回复集合（按时间正序）
     */
    public List<BlogComment> selectFrontRepliesByRootIds(@Param("articleId") Long articleId, @Param("rootIds") List<Long> rootIds);

    /**
     * 新增博客评论
     * 
     * @param blogComment 博客评论
     * @return 结果
     */
    public int insertBlogComment(BlogComment blogComment);

    /**
     * 修改博客评论
     * 
     * @param blogComment 博客评论
     * @return 结果
     */
    public int updateBlogComment(BlogComment blogComment);

    /**
     * 批量删除博客评论
     * 
     * @param ids 需要删除的博客评论主键集合
     * @return 结果
     */
    public int deleteBlogCommentByIds(Long[] ids);

    /** 递归取一批评论及其全部后代（删除/拒绝父评论时连带处理，避免孤儿回复） */
    public List<BlogComment> selectCommentThreadByIds(Long[] ids);

    /**
     * 删除博客评论信息
     * 
     * @param id 博客评论主键
     * @return 结果
     */
    public int deleteBlogCommentById(Long id);

    /**
     * 按文章批量删除评论（彻底删除回收站文章时级联清理）
     *
     * @param articleIds 文章ID数组
     * @return 结果
     */
    public int deleteBlogCommentByArticleIds(Long[] articleIds);

    /**
     * 统计博客评论数量
     * 
     * @param blogComment 查询条件
     * @return 评论数量
     */
    public Long selectBlogCommentCount(BlogComment blogComment);
}