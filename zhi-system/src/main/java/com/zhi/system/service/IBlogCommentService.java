package com.zhi.system.service;

import java.util.List;
import com.zhi.system.domain.BlogComment;

/**
 * 博客评论Service接口
 * 
 * @author nevell
 */
public interface IBlogCommentService 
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
     * 查询当前页顶级评论线程下的全部已发布回复（含楼中楼）
     *
     * @param articleId 文章ID
     * @param rootIds 当前页顶级评论ID
     * @return 回复集合
     */
    public List<BlogComment> selectFrontRepliesByRootIds(Long articleId, List<Long> rootIds);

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

    /**
     * 删除博客评论信息
     * 
     * @param id 博客评论主键
     * @return 结果
     */
    public int deleteBlogCommentById(Long id);
    
    /**
     * 审核通过博客评论
     * 
     * @param ids 需要审核通过的博客评论主键集合
     * @return 结果
     */
    public int auditBlogCommentByIds(Long[] ids);
    
    /**
     * 审核拒绝博客评论
     *
     * @param ids 需要审核拒绝的博客评论主键集合
     * @return 结果
     */
    public int rejectBlogCommentByIds(Long[] ids);

    /**
     * 统计博客评论数量
     *
     * @param blogComment 查询条件
     * @return 评论数量
     */
    public Long selectBlogCommentCount(BlogComment blogComment);
}